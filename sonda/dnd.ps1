(Get-CimInstance Win32_OperatingSystem) | Format-List Caption, BuildNumber
"explorer: $((Get-Process explorer -ErrorAction SilentlyContinue).Count) sessao: $((Get-Process -Id $PID).SessionId)"
Add-Type @"
using System; using System.Runtime.InteropServices;
[ComImport, Guid("6bff4732-81ec-4ffb-ae67-b6c1bc29631f"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
public interface IQuietHoursSettings {
  [PreserveSig] int GetUserSelectedProfile([MarshalAs(UnmanagedType.LPWStr)] out string id);
  [PreserveSig] int SetUserSelectedProfile([MarshalAs(UnmanagedType.LPWStr)] string id);
}
public static class Dnd {
  [DllImport("ntdll.dll")] static extern int NtQueryWnfStateData(ref ulong name, IntPtr t, IntPtr s, out uint stamp, byte[] buf, ref uint size);
  static object Make() { return Activator.CreateInstance(Type.GetTypeFromCLSID(new Guid("f53321fa-34f8-4b7f-b9a3-361877cb94cf"))); }
  public static string Get() { string p; int r = ((IQuietHoursSettings)Make()).GetUserSelectedProfile(out p); return r.ToString("x") + " " + p; }
  public static string Set(string p) { return ((IQuietHoursSettings)Make()).SetUserSelectedProfile(p).ToString("x"); }
  public static string Wnf() { ulong n = 0x0D83063EA3BF1C75; uint st; uint size = 4; var b = new byte[4]; int r = NtQueryWnfStateData(ref n, IntPtr.Zero, IntPtr.Zero, out st, b, ref size); return r.ToString("x") + " " + BitConverter.ToInt32(b, 0); }
}
"@

$P = "Microsoft.QuietHoursProfile.PriorityOnly"; $O = "Microsoft.QuietHoursProfile.Unrestricted"
$w = [Diagnostics.Stopwatch]::StartNew()
function Watch($want, $ms) {
  $s = [Diagnostics.Stopwatch]::StartNew(); $last = ""; $line = ""
  while ($s.ElapsedMilliseconds -lt $ms) {
    $g = [Dnd]::Get().Split(".")[-1] + "/wnf" + [Dnd]::Wnf().Split(" ")[-1]
    if ($g -ne $last) { $line += " +$($s.ElapsedMilliseconds)ms=$g"; $last = $g }
    Start-Sleep -Milliseconds 20
  }
  $line
}
"primeira leitura $([Dnd]::Get()) em $($w.ElapsedMilliseconds)ms"
"PRIMEIRO liga: $([Dnd]::Set($P)) $(Watch $P 8000)"
"PRIMEIRO desliga: $([Dnd]::Set($O)) $(Watch $O 8000)"
foreach ($gap in 0, 50, 200, 500, 1000, 2000) {
  $a = [Dnd]::Set($P); Start-Sleep -Milliseconds $gap; $seen = [Dnd]::Get().Split(".")[-1]
  $b = [Dnd]::Set($O); "liga $a, espera $gap (via $seen), desliga $b :$(Watch $O 4000)"
  if ([Dnd]::Get() -notmatch "Unrestricted") { "  PERDIDO; repete: $([Dnd]::Set($O)) $(Watch $O 4000)" }
}
