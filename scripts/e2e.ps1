param([string]$Base = "http://127.0.0.1:8080")

$script:pass = 0
$script:fail = 0
$script:lines = New-Object System.Collections.Generic.List[string]
$sessions = @{}
$accounts = @{ 1 = "s001"; 2 = "s002"; 3 = "s003"; 4 = "s004"; 5 = "s005"; 6 = "m001"; 7 = "a001"; 8 = "s006" }
foreach ($id in $accounts.Keys) {
    $login = Invoke-RestMethod -Method Post -Uri "$Base/api/auth/login" -ContentType "application/json" `
        -Body (@{ login = $accounts[$id]; password = "123456" } | ConvertTo-Json -Compress) -SessionVariable session
    if ($login.code -ne 0) { throw "Could not sign in as $($accounts[$id])" }
    $sessions[$id] = $session
}

function Api {
    param([string]$Method, [string]$Path, $Body, [int]$Actor = 0)
    $p = @{ Method = $Method; Uri = "$Base$Path"; TimeoutSec = 20 }
    if ($Actor -eq 0) {
        $Actor = if ($Body.userId) { $Body.userId } elseif ($Body.handlerId) { $Body.handlerId } else { 6 }
    }
    if ($Actor -gt 0) { $p.WebSession = $sessions[$Actor] }
    if ($null -ne $Body) {
        $p.ContentType = "application/json; charset=utf-8"
        $p.Body = ($Body | ConvertTo-Json -Compress -Depth 6)
    }
    try { return Invoke-RestMethod @p }
    catch {
        $msg = $_.Exception.Message
        if ($_.ErrorDetails -and $_.ErrorDetails.Message) { $msg = $_.ErrorDetails.Message }
        return [pscustomobject]@{ code = -1; status = [int]$_.Exception.Response.StatusCode; message = $msg; data = $null }
    }
}

function Note { param([string]$Text) $script:lines.Add("  - " + $Text) | Out-Null }

function Check {
    param([string]$Name, $Actual, $Expected)
    $a = "$Actual"
    $e = "$Expected"
    $actualNumber = 0.0d
    $expectedNumber = 0.0d
    $numericMatch = [decimal]::TryParse($a, [ref]$actualNumber) -and
        [decimal]::TryParse($e, [ref]$expectedNumber) -and $actualNumber -eq $expectedNumber
    if ($a -eq $e -or $numericMatch) {
        $script:pass++
        $script:lines.Add("PASS  $Name = $a") | Out-Null
    } else {
        $script:fail++
        $script:lines.Add("FAIL  $Name expected=$e actual=$a") | Out-Null
    }
}

function Section { param([string]$Title) $script:lines.Add("") | Out-Null; $script:lines.Add("== $Title ==") | Out-Null }

# ---------- Phase A: base rules ----------
Section "A0 reset"
(Check "clock.reset.code" (Api POST "/api/clock/reset" $null).code 0)

Section "A2 timeout (15 min, credit -10, 4.00 penalty, idempotent)"
$r = Api POST "/api/seats/2/reserve" @{ userId = 2 }
Check "reserve.A02.code" $r.code 0
Check "reserve.A02.unitPrice" $r.data.unitPrice "4.00"
$rid = $r.data.id
Check "clock.advance20" (Api PUT "/api/clock" @{ advanceMinutes = 20 }).data.offsetSeconds 1200
$resv = (Api GET "/api/reservations/$rid" $null 2).data
Check "timeout.immediateAfterClockAdvance" $resv.status "EXPIRED"
$seat2 = (Api GET "/api/seats" $null).data | Where-Object { $_.id -eq 2 }
Check "timeout.seat" $seat2.status "FREE"
Check "timeout.runAgain.handled" (Api POST "/api/timeout/run" $null).data 0
$u = (Api GET "/api/users/me" $null 2).data
Check "timeout.user2.credit" $u.credit 90
$resv = (Api GET "/api/reservations/$rid" $null 2).data
Check "timeout.reservation.status" $resv.status "EXPIRED"
$dash0 = (Api GET "/api/dashboard" $null).data
Check "timeout.orders" $dash0.orders 1
Check "timeout.revenue" $dash0.revenue "4.00"

Section "A3 usage billing 30 minutes at 4.00 -> 2.00"
$r = Api POST "/api/seats/1/reserve" @{ userId = 1 }
Check "reserve.A01.code" $r.code 0
$rid1 = $r.data.id
Check "checkin.A01" (Api POST "/api/reservations/$rid1/checkin" @{ userId = 1 }).data.status "IN_USE"
(Check "clock.advance30" (Api PUT "/api/clock" @{ advanceMinutes = 30 }).data.offsetSeconds 3000)
$bill = (Api POST "/api/reservations/$rid1/checkout" @{ userId = 1 }).data
Check "usage.minutes" $bill.minutes 30
Check "usage.unitPrice" $bill.unitPrice "4.00"
Check "usage.amount" $bill.amount "2.00"
Check "usage.kind" $bill.kind "USAGE"
Check "usage.source" $bill.source "CLOUD"

Section "A4 monthly card 60 minutes -> 0.00"
$r = Api POST "/api/seats/3/reserve" @{ userId = 3 }
Check "reserve.A03.code" $r.code 0
$rid2 = $r.data.id
(Api POST "/api/reservations/$rid2/checkin" @{ userId = 3 }) | Out-Null
(Api PUT "/api/clock" @{ advanceMinutes = 60 }) | Out-Null
$bill2 = (Api POST "/api/reservations/$rid2/checkout" @{ userId = 3 }).data
Check "monthly.amount" $bill2.amount "0.00"
Check "monthly.cardType" $bill2.cardType "MONTHLY"
Check "monthly.minutes" $bill2.minutes 60

Section "A5 day pass: first 30.00 then 0.00 same day"
$r = Api POST "/api/seats/4/reserve" @{ userId = 4 }
Check "reserve.A04.code" $r.code 0
$rid3 = $r.data.id
(Api POST "/api/reservations/$rid3/checkin" @{ userId = 4 }) | Out-Null
(Api PUT "/api/clock" @{ advanceMinutes = 30 }) | Out-Null
$bill3 = (Api POST "/api/reservations/$rid3/checkout" @{ userId = 4 }).data
Check "daypass.cardType" $bill3.cardType "DAY"
Check "daypass.kind" $bill3.kind "DAY_CARD"
Check "daypass.firstAmount" $bill3.amount "30.00"
Check "daypass.minutes" $bill3.minutes 30
$r = Api POST "/api/seats/4/reserve" @{ userId = 4 }
Check "daypass.second.code" $r.code 0
$rid4 = $r.data.id
(Api POST "/api/reservations/$rid4/checkin" @{ userId = 4 }) | Out-Null
(Api PUT "/api/clock" @{ advanceMinutes = 20 }) | Out-Null
$bill4 = (Api POST "/api/reservations/$rid4/checkout" @{ userId = 4 }).data
Check "daypass.second.amount" $bill4.amount "0.00"
Check "daypass.second.minutes" $bill4.minutes 20

Section "A6 temp leave keeps seat occupied"
$r = Api POST "/api/seats/5/reserve" @{ userId = 1 }
Check "reserve.A05.code" $r.code 0
$rid5 = $r.data.id
(Api POST "/api/reservations/$rid5/checkin" @{ userId = 1 }) | Out-Null
$lv = (Api POST "/api/reservations/$rid5/leave" @{ userId = 1 }).data
Check "leave.reservation.status" $lv.status "TEMP_LEAVE"
$seat5 = (Api GET "/api/seats" $null).data | Where-Object { $_.id -eq 5 }
Check "leave.seat.leaveFlag" $seat5.leaveFlag "True"
Check "leave.seat.stillOccupied" $seat5.status "IN_USE"
Check "leave.otherCantReserve.code" (Api POST "/api/seats/5/reserve" @{ userId = 2 }).code -1
Check "endleave.status" (Api POST "/api/reservations/$rid5/end-leave" @{ userId = 1 }).data.status "IN_USE"
(Api POST "/api/reservations/$rid5/checkout" @{ userId = 1 }) | Out-Null

Section "A7 low credit cannot reserve (55 < 60)"
Check "credit55.reserve.code" (Api POST "/api/seats/6/reserve" @{ userId = 5 }).code -1

Section "A7b negative balance blocks a member with sufficient credit"
$negative = (Api GET "/api/users/me" $null 8).data
Check "negative.credit" $negative.credit 100
Check "negative.balance" $negative.balance -5
Check "negative.reserve.status" (Api POST "/api/seats/6/reserve" $null 8).status 400
$seat6 = (Api GET "/api/seats" $null).data | Where-Object { $_.id -eq 6 }
Check "negative.seatRemainsFree" $seat6.status "FREE"

Section "A8 complaint needs a result"
$c = (Api POST "/api/complaints" @{ userId = 1; content = "Seat lamp is broken" }).data
Check "complaint.status" $c.status "PENDING"
Check "complaint.handleEmpty.code" (Api POST "/api/complaints/$($c.id)/handle" @{ handlerId = 6; result = "" }).code -1
$h = (Api POST "/api/complaints/$($c.id)/handle" @{ handlerId = 6; result = "Lamp replaced" }).data
Check "complaint.handled.status" $h.status "DONE"

Section "A9 cloud quote"
$q = (Api POST "/api/cloud/quote" @{ unitPrice = 4.00; minutes = 30 }).data
Check "quote.amount" $q.amount "2.00"
Note ("quote.source=" + $q.source)

Section "A10 dashboard consistency"
$d = (Api GET "/api/dashboard" $null).data
Check "dash.orders" $d.orders 6
Check "dash.revenue" $d.revenue "36.00"
Check "dash.avgTicket" $d.avgTicket "6.00"
Check "dash.repeatUsers" $d.repeatUsers 2

# ---------- Phase B: occupancy surge ----------
Section "B1 occupy 9 of 10"
$r = Api POST "/api/seats/10/reserve" @{ userId = 1 }
Check "reserve.A10.code" $r.code 0
$ridA = $r.data.id
Check "A10.snapshotPrice" $r.data.unitPrice "4.00"
(Api POST "/api/reservations/$ridA/checkin" @{ userId = 1 }) | Out-Null
(Api PUT "/api/clock" @{ advanceMinutes = 30 }) | Out-Null
$users = @(2, 3, 4)
$i = 0
foreach ($seat in @(1, 2, 3, 4, 6, 7, 8, 9)) {
    $uid = $users[$i % 3]
    $rr = Api POST "/api/seats/$seat/reserve" @{ userId = $uid }
    if ($rr.code -ne 0) { Check "B1.reserve.seat$seat" $rr.code 0 }
    $i++
}
$ps = (Api GET "/api/pricing/status" $null).data
Check "pricing.occupied" $ps.occupied 9
Check "pricing.total" $ps.total 10
Check "pricing.rate" $ps.occupancyRate "0.9000"
Check "pricing.shouldChange" $ps.shouldChange "True"
Check "pricing.expected" $ps.expectedPrice "4.80"

Section "B2 adjust price to 4.80 and write one record"
Check "anonymous.dashboard.forbidden" (Api GET "/api/dashboard" $null -1).status 401
Check "member.dashboard.forbidden" (Api GET "/api/dashboard" $null 1).status 403
Check "member.pricingStatus.forbidden" (Api GET "/api/pricing/status" $null 1).status 403
Check "member.pricingExport.forbidden" (Api GET "/api/pricing/changes/export" $null 1).status 403
Check "member.clock.forbidden" (Api PUT "/api/clock" @{ advanceMinutes = 20 } 1).status 403
Check "member.timeout.forbidden" (Api POST "/api/timeout/run" $null 1).status 403
Check "member.forgedOperator.forbidden" (Api POST "/api/pricing/adjust" @{ operatorId = 6 } 1).status 403
Check "admin.pricing.forbidden" (Api GET "/api/pricing/status" $null 7).status 403
$adj = (Api POST "/api/pricing/adjust" $null 6)
Check "adjust.code" $adj.code 0
$ps2 = (Api GET "/api/pricing/status" $null).data
Check "pricing.after.current" $ps2.currentPrice "4.80"
Check "pricing.after.shouldChange" $ps2.shouldChange "False"
$changes = (Api GET "/api/pricing/changes" $null).data
Check "changes.count" @($changes).Count 1

Section "B3 usage started before the surge still pays 4.00"
$billA = (Api POST "/api/reservations/$ridA/checkout" @{ userId = 1 }).data
Check "miduse.minutes" $billA.minutes 30
Check "miduse.unitPrice" $billA.unitPrice "4.00"
Check "miduse.amount" $billA.amount "2.00"

Section "B4 new usage after the surge takes 4.80"
$r = Api POST "/api/seats/10/reserve" @{ userId = 2 }
Check "newuse.code" $r.code 0
Check "newuse.unitPrice" $r.data.unitPrice "4.80"

Section "B5 export csv"
try {
    $csv = Invoke-WebRequest -Uri "$Base/api/pricing/changes/export" -UseBasicParsing -TimeoutSec 20 -WebSession $sessions[6]
    Check "export.status" $csv.StatusCode 200
    $text = $csv.Content
    Check "export.headerFields" (($text -split "`r?`n")[0].Split(",").Count) 8
    Check "export.hasSurgeRow" ($text -like "*,9,10,90%,4.00,4.80,*") "True"
} catch {
    Check "export.status" $_.Exception.Message 200
}

Section "B6 final dashboard"
$d2 = (Api GET "/api/dashboard" $null).data
Note ("orders=" + $d2.orders + " revenue=" + $d2.revenue + " avgTicket=" + $d2.avgTicket + " repeatUsers=" + $d2.repeatUsers + " occupied=" + $d2.occupied + "/" + $d2.total + " rate=" + $d2.occupancyRate + " price=" + $d2.currentPrice)

Section "C1 late check-in commits penalty and releases seat"
$before = (Api GET "/api/users/me" $null 2).data
(Api PUT "/api/clock" @{ advanceMinutes = 20 }) | Out-Null
Check "late.checkin.rejected" (Api POST "/api/reservations/$($r.data.id)/checkin" @{ userId = 2 }).status 400
$lateSeat = (Api GET "/api/seats" $null).data | Where-Object { $_.id -eq 10 }
Check "late.seat" $lateSeat.status "FREE"
Check "late.credit" (Api GET "/api/users/me" $null 2).data.credit ($before.credit - 10)
$lateBill = (Api GET "/api/bills" $null 2).data | Select-Object -First 1
Check "late.fee" $lateBill.amount "4.80"

Section "C2 monthly card purchase and no duplicate charge"
$before = (Api GET "/api/users/me" $null 1).data
$price = (Api GET "/api/monthly-card" $null 1).data
$purchase = Api POST "/api/monthly-card" $null 1
Check "monthly.purchase.code" $purchase.code 0
Check "monthly.purchase.balance" $purchase.data.balance ([decimal]$before.balance - [decimal]$price)
Check "monthly.duplicate.rejected" (Api POST "/api/monthly-card" $null 1).status 400
$purchaseBills = (Api GET "/api/bills" $null 1).data | Where-Object { $_.kind -eq "MONTHLY_CARD" }
Check "monthly.purchase.oneBill" @($purchaseBills).Count 1
Check "monthly.purchase.billAmount" $purchaseBills.amount $price

$script:lines.Add("")
$script:lines.Add("SUMMARY pass=$script:pass fail=$script:fail")
$script:lines | ForEach-Object { Write-Output $_ }
if ($script:fail -gt 0) { exit 1 }
