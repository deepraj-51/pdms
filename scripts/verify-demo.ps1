$ErrorActionPreference="Stop"
Set-Location (Split-Path $PSScriptRoot)
$pw=(Get-Content .env.demo -Raw | ConvertFrom-StringData).DEMO_PASSWORD
$base='http://127.0.0.1:8081/api/v1'
foreach($pair in @('admin','student1','recruiter1')){
    $login=Invoke-RestMethod -Method Post "$base/auth/login" -ContentType 'application/json' -Body (@{email="$pair@example.invalid";password=$pw}|ConvertTo-Json)
    $headers=@{Authorization="Bearer "+$login.accessToken}
    $me=Invoke-RestMethod "$base/users/me" -Headers $headers
    if (!$me.profileConfigured -or $me.email -ne "$pair@example.invalid"){throw 'Profile missing'}
    $dash=Invoke-RestMethod "$base/dashboard/$($pair.TrimEnd('1'))" -Headers $headers
    if (!$dash) { throw 'Dashboard missing' }
    Write-Output "$pair dashboard ok"
    if ($pair -eq "admin"){
        $list=Invoke-RestMethod "$base/users?role=STUDENT&profileConfigured=false" -Headers $headers
        if($list.totalElements -ne 1){throw 'Filter failed'}
        $linked=Invoke-RestMethod "$base/users?role=COMPANY_RECRUITER&profileConfigured=true" -Headers $headers
        if($linked.totalElements -ne 5){throw 'Recruiter filter failed'}
        Write-Output 'Account filters OK'
    }
}
