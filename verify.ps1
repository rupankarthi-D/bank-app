# Reusable end-to-end smoke test for a running SecureBank server (default: http://localhost:8080)
param([string]$BaseUrl = "http://localhost:8080")

function Invoke-Code {
    param([string]$Method, [string]$Url, [string]$Token = "", [string]$Body = "")
    try {
        $req = [System.Net.HttpWebRequest]::Create($Url)
        $req.Method = $Method
        $req.Timeout = 5000
        if ($Token) { $req.Headers.Add("Authorization", "Bearer $Token") }
        if ($Body) {
            $req.ContentType = "application/json"
            $bytes = [System.Text.Encoding]::UTF8.GetBytes($Body)
            $req.ContentLength = $bytes.Length
            $s = $req.GetRequestStream(); $s.Write($bytes, 0, $bytes.Length); $s.Close()
        }
        $resp = $req.GetResponse()
        $bodyOut = (New-Object System.IO.StreamReader($resp.GetResponseStream())).ReadToEnd()
        $code = [int]$resp.StatusCode; $resp.Close()
        return @{ Code = $code; Body = $bodyOut }
    } catch [System.Net.WebException] {
        if ($_.Exception.Response) {
            $resp = $_.Exception.Response
            $bodyOut = (New-Object System.IO.StreamReader($resp.GetResponseStream())).ReadToEnd()
            $code = [int]$resp.StatusCode; $resp.Close()
            return @{ Code = $code; Body = $bodyOut }
        }
        return @{ Code = 0; Body = $_.Exception.Message }
    }
}

$passed = 0; $failed = 0
function Assert-Status([string]$Name, [int]$Actual, [int]$Expected) {
    if ($Actual -eq $Expected) { Write-Host "PASS: $Name -> $Actual"; $script:passed++ }
    else { Write-Host "FAIL: $Name -> got $Actual, expected $Expected"; $script:failed++ }
}

Assert-Status "GET /api/health" (Invoke-Code "GET" "$BaseUrl/api/health").Code 200
Assert-Status "GET /api/v1/health" (Invoke-Code "GET" "$BaseUrl/api/v1/health").Code 200
Assert-Status "GET /api/v1/accounts (no auth)" (Invoke-Code "GET" "$BaseUrl/api/v1/accounts").Code 401
Assert-Status "POST /api/v1/auth/login (bad password)" (Invoke-Code "POST" "$BaseUrl/api/v1/auth/login" "" '{"email":"admin@bank.local","password":"WRONG"}').Code 401

$adminRes = Invoke-Code "POST" "$BaseUrl/api/v1/auth/login" "" '{"email":"admin@bank.local","password":"admin123"}'
$tellerRes = Invoke-Code "POST" "$BaseUrl/api/v1/auth/login" "" '{"email":"teller@bank.local","password":"teller123"}'
$custRes = Invoke-Code "POST" "$BaseUrl/api/v1/auth/login" "" '{"email":"alice@mail.com","password":"alice123"}'

Assert-Status "POST /api/v1/auth/login (ADMIN)" $adminRes.Code 200
Assert-Status "POST /api/v1/auth/login (TELLER)" $tellerRes.Code 200
Assert-Status "POST /api/v1/auth/login (CUSTOMER)" $custRes.Code 200

$admin = ($adminRes.Body | ConvertFrom-Json).token
$teller = ($tellerRes.Body | ConvertFrom-Json).token
$cust = ($custRes.Body | ConvertFrom-Json).token

# Flip a character inside the signature body (avoiding the final char's unused base64url padding bits)
$sigFlipPos = $admin.Length - 10
$sigFlipChar = if ($admin[$sigFlipPos] -eq "A") { "B" } else { "A" }
$bad = $admin.Substring(0, $sigFlipPos) + $sigFlipChar + $admin.Substring($sigFlipPos + 1)
Assert-Status "GET /api/v1/accounts (tampered JWT)" (Invoke-Code "GET" "$BaseUrl/api/v1/accounts" $bad).Code 401
Assert-Status "CUSTOMER GET /api/v1/accounts" (Invoke-Code "GET" "$BaseUrl/api/v1/accounts" $cust).Code 200
Assert-Status "CUSTOMER POST /api/v1/transactions/deposit" (Invoke-Code "POST" "$BaseUrl/api/v1/transactions/deposit" $cust '{"accountNumber":"ACC1001","amount":1}').Code 403
Assert-Status "CUSTOMER GET /api/v1/reports/totals-by-type" (Invoke-Code "GET" "$BaseUrl/api/v1/reports/totals-by-type" $cust).Code 403
Assert-Status "CUSTOMER DELETE /api/v1/accounts/ACC1001" (Invoke-Code "DELETE" "$BaseUrl/api/v1/accounts/ACC1001" $cust).Code 403
Assert-Status "TELLER GET /api/v1/reports/totals-by-type" (Invoke-Code "GET" "$BaseUrl/api/v1/reports/totals-by-type" $teller).Code 200
Assert-Status "TELLER DELETE /api/v1/accounts/ACC1001" (Invoke-Code "DELETE" "$BaseUrl/api/v1/accounts/ACC1001" $teller).Code 403
Assert-Status "ADMIN GET /api/v1/reports/totals-by-type" (Invoke-Code "GET" "$BaseUrl/api/v1/reports/totals-by-type" $admin).Code 200

Write-Host "`nSUMMARY: $passed PASSED, $failed FAILED"
if ($failed -gt 0) { exit 1 }
