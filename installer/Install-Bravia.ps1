# Optional Windows installer for the signed 3.21 release. No service stays on the PC.
[CmdletBinding()]
param([switch]$CheckOnly)
$ErrorActionPreference='Stop'
$adb=(Get-Command adb.exe -ErrorAction SilentlyContinue | Select-Object -First 1).Source
if(!$adb){
    foreach($dir in @("$env:USERPROFILE\.android","$env:LOCALAPPDATA\Android\Sdk",$env:ANDROID_HOME)){
        if($dir -and (Test-Path -LiteralPath "$dir\platform-tools\adb.exe")){
            $adb=Join-Path $dir 'platform-tools\adb.exe'
            break
        }
    }
}
if(!$adb){throw 'Android platform-tools is required for this optional USB installer.'}
$phoneApk=Join-Path $PSScriptRoot 'BRAVIA-Remote-3.21.apk'
$tvApk=Join-Path $PSScriptRoot 'BRAVIA-Link-TV-3.21.apk'
function Test-BraviaPackageFiles {
    if((Get-FileHash -LiteralPath $phoneApk -Algorithm SHA256).Hash -ne '845CA884A5165029DC6C633D61C217FAA28BA524FF796F0FAAA2F02CBB797D12' -or
       (Get-FileHash -LiteralPath $tvApk -Algorithm SHA256).Hash -ne 'D663C217DED868843DFA17FD93A4186F8A87036A0A050A11222276BE9E8B4CBB'){
        throw 'Files differ from the signed release. Installation cancelled.'
    }
}
Test-BraviaPackageFiles
$devices=@(& $adb devices | ForEach-Object {
    if($_ -match '^([^\s]+)\s+device\s*$'){
        $serial=$Matches[1]
        $traits=(& $adb -s $serial shell getprop ro.build.characteristics | Out-String).Trim()
        $model=(& $adb -s $serial shell getprop ro.product.model | Out-String).Trim()
        $sdk=(& $adb -s $serial shell getprop ro.build.version.sdk | Out-String).Trim()
        if(!$model -or !$traits -or $sdk -notmatch '^\d+$' -or [int]$sdk -lt 26){throw 'Unexpected device. Check connected Android devices.'}
        [pscustomobject]@{Serial=$serial;Model=$model;TV=($traits.Split(',') -contains 'tv');Api=[int]$sdk}
    }
})
$phone=@($devices|Where-Object {!$_.TV})
$tv=@($devices|Where-Object {$_.TV})
if($phone.Count -ne 1 -or $tv.Count -ne 1){throw 'Connect exactly one authorized phone and one authorized TV using ADB.'}
$phone=$phone[0];$tv=$tv[0]
$message="Phone  $($phone.Model)    |    TV  $($tv.Model)"
if($CheckOnly){Write-Output "Verified release APKs and detected $message";return}
Add-Type -AssemblyName System.Windows.Forms
$form=New-Object System.Windows.Forms.Form
$form.Text='BRAVIA Remote 3.21'
$form.StartPosition='CenterScreen'
$form.FormBorderStyle='FixedDialog'
$form.MaximizeBox=$false
$form.MinimizeBox=$false
$form.AutoScaleMode='Dpi'
$form.ClientSize=New-Object System.Drawing.Size(556,452)
$form.Font=New-Object System.Drawing.Font('Segoe UI',10)
$note=New-Object System.Windows.Forms.Label
$note.SetBounds(22,16,512,196)
$note.Text=@"
$message

Install both apps with notifications, TV photos, TV audio capture and screen wake (Android 14+). This can restore permissions you turned off. Screen sharing still requires consent each time.

Pairing stays saved. Change access in phone Settings > Permissions.

Optional TV permissions for BRAVIA Link on this TV only
"@
$form.Controls.Add($note)
function New-BraviaOption($top,$height,$label){
    $option=New-Object System.Windows.Forms.CheckBox
    $option.SetBounds(22,$top,512,$height)
    $option.Text=$label
    $option.UseMnemonic=$false
    $form.Controls.Add($option)
    return $option
}
$pointer=New-BraviaOption 206 74 "Prepare cursor overlay and allow restricted settings. Android asks before Cursor & Lock can read screen content, see typed text and perform gestures."
$usage=New-BraviaOption 285 30 "Read TV app usage for activity and limits"
$media=New-BraviaOption 319 30 "Read TV notifications for playback details"
$updates=New-BraviaOption 353 30 "Request app installs for receiver updates from the phone"
$cancel=New-Object System.Windows.Forms.Button
$cancel.Text='Cancel'
$cancel.SetBounds(282,397,105,39)
$cancel.DialogResult='Cancel'
$form.CancelButton=$cancel
$form.Controls.Add($cancel)
$install=New-Object System.Windows.Forms.Button
$install.Text='Install'
$install.SetBounds(401,397,130,39)
$install.DialogResult='OK'
$form.Controls.Add($install)
try{
    if($form.ShowDialog() -ne [Windows.Forms.DialogResult]::OK){return}
    $setupPointer=$pointer.Checked
    $allowUsage=$usage.Checked
    $allowPlayback=$media.Checked
    $allowUpdates=$updates.Checked
}finally{$form.Dispose()}
Test-BraviaPackageFiles
function Install-BraviaPackage($target,$file){
    $result=(& $adb -s $target.Serial install -r -g $file | Out-String)
    if($LASTEXITCODE -ne 0 -or $result -notmatch 'Success'){throw "Install failed on $($target.Model). $result"}
}
Install-BraviaPackage $tv $tvApk
Install-BraviaPackage $phone $phoneApk
function Set-BraviaAccess($op){
    & $adb -s $tv.Serial shell cmd appops set --user $tvUser com.tvcontrol.hub $op allow
    if($LASTEXITCODE -ne 0){Write-Warning "Check $op on the TV."}
}
$tvUser=(& $adb -s $tv.Serial shell am get-current-user | Out-String).Trim()
if($tvUser -notmatch '^\d+$'){throw 'Unable to identify the current TV user. Check permissions in BRAVIA Remote.'}
if($tv.Api -ge 34){Set-BraviaAccess TURN_SCREEN_ON}
if($allowUsage){Set-BraviaAccess GET_USAGE_STATS}
if($allowUpdates){Set-BraviaAccess REQUEST_INSTALL_PACKAGES}
if($allowPlayback){
    & $adb -s $tv.Serial shell cmd notification allow_listener com.tvcontrol.hub/com.tvcontrol.hub.Playback $tvUser
    if($LASTEXITCODE -ne 0){Write-Warning 'Check notification access on your TV.'}
}
& $adb -s $tv.Serial shell am broadcast --user $tvUser -a com.tvcontrol.hub.START -n com.tvcontrol.hub/.ReceiverBoot | Out-Null
if($setupPointer){
    Set-BraviaAccess SYSTEM_ALERT_WINDOW
    $services=(& $adb -s $tv.Serial shell settings --user $tvUser get secure enabled_accessibility_services | Out-String).Trim()
    if($LASTEXITCODE -eq 0 -and $services -notmatch '(^|:)com\.tvcontrol\.hub/(com\.tvcontrol\.hub)?\.CursorGuardService(:|$)'){
        if($tv.Api -ge 33 -and $tvUser -eq '0'){
            $owners=(& $adb -s $tv.Serial shell dpm list-owners | Out-String).Trim()
            if($owners -eq 'no owners'){
                $restricted=(& $adb -s $tv.Serial shell cmd appops get --user $tvUser com.tvcontrol.hub ACCESS_RESTRICTED_SETTINGS | Out-String)
                if($restricted -match 'ACCESS_RESTRICTED_SETTINGS: deny'){Set-BraviaAccess ACCESS_RESTRICTED_SETTINGS}
            }
        }
        Write-Output 'On your TV choose BRAVIA Link Cursor & Lock to review Android accessibility consent.'
        & $adb -s $tv.Serial shell am start --user $tvUser -a android.settings.ACCESSIBILITY_SETTINGS
    }
}
& $adb -s $phone.Serial shell am start -n com.tvcontrol.remote/.MainActivity
Write-Output 'Both apps installed. Review Settings > Permissions for Android approvals.'
