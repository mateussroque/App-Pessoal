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
try {
  "antes: $([Dnd]::Get()) | wnf $([Dnd]::Wnf())"
  foreach ($p in "PriorityOnly","AlarmsOnly","Unrestricted") {
    "liga $p : $([Dnd]::Set("Microsoft.QuietHoursProfile.$p"))"
    foreach ($i in 1..4) { Start-Sleep -Milliseconds 700; "  $([Dnd]::Get()) | wnf $([Dnd]::Wnf())" }
  }
} catch { "ERRO: $_"; exit 1 }
