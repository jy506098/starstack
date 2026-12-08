// UNINSTALL.exe: removes the app folder, shortcuts and the registry entry.
//
// Windows locks a running executable, so this program cannot delete the file
// it is running from. Three-stage pattern:
//   1. the launched copy copies itself to %TEMP% and starts the helper;
//   2. the helper deletes everything in the install folder EXCEPT
//      UNINSTALL.exe, then schedules a delayed `rmdir` (cmd) that runs a few
//      seconds later — by then this process has exited and the exe is
//      unlocked;
//   3. the delayed rmdir removes UNINSTALL.exe and the folder itself.
using System;
using System.Diagnostics;
using System.IO;
using System.Threading;
using Microsoft.Win32;

class Uninstaller {
    const string RegPath = @"Software\Microsoft\Windows\CurrentVersion\Uninstall\StarStack";

    [STAThread]
    static void Main(string[] args) {
        Console.OutputEncoding = System.Text.Encoding.UTF8;

        // Stage 2/3 helper: destination passed as argument.
        if (args.Length > 0 && args[0] == "helper") {
            Helper(args[1]);
            return;
        }

        string dest = args.Length > 0 ? args[0] : null;
        if (dest == null) {
            var key = Registry.CurrentUser.OpenSubKey(RegPath, false);
            dest = (key == null ? null : key.GetValue("InstallLocation") as string);
            if (string.IsNullOrEmpty(dest))
                dest = Path.Combine(Environment.GetFolderPath(
                        Environment.SpecialFolder.LocalApplicationData), "Programs", "StarStack");
        }

        string self = Process.GetCurrentProcess().MainModule.FileName;
        string tmp = Path.Combine(Path.GetTempPath(), "StarStackUninstall.exe");
        try {
            File.Copy(self, tmp, true);
            var psi = new ProcessStartInfo(tmp, "helper \"" + dest + "\"");
            psi.UseShellExecute = false;
            psi.CreateNoWindow = true;
            Process.Start(psi);
        } catch (Exception ex) {
            Console.WriteLine("cleanup helper failed (" + ex.Message + "), removing directly...");
            Helper(dest);
        }
        Console.WriteLine("StarStack 正在卸载...");
    }

    static void Helper(string dest) {
        Console.WriteLine("[1/3] stopping app and removing files...");
        try { foreach (var p in Process.GetProcessesByName("StarStack")) p.Kill(); } catch {}
        Thread.Sleep(1200);

        try {
            if (Directory.Exists(dest)) {
                foreach (var f in Directory.GetFiles(dest)) {
                    if (string.Equals(Path.GetFileName(f), "UNINSTALL.exe",
                            StringComparison.OrdinalIgnoreCase)) continue;
                    try { File.Delete(f); } catch {}
                }
                foreach (var d in Directory.GetDirectories(dest)) {
                    try { Directory.Delete(d, true); } catch {}
                }
            }
        } catch (Exception ex) { Console.WriteLine("files: " + ex.Message); }

        Console.WriteLine("[2/3] removing shortcuts...");
        try {
            File.Delete(Path.Combine(Environment.GetFolderPath(
                    Environment.SpecialFolder.DesktopDirectory), "StarStack.lnk"));
            Directory.Delete(Path.Combine(Environment.GetFolderPath(
                    Environment.SpecialFolder.Programs), "StarStack"), true);
        } catch {}

        Console.WriteLine("[3/3] removing registry entry...");
        try {
            var uninstall = Registry.CurrentUser.OpenSubKey(
                    @"Software\Microsoft\Windows\CurrentVersion\Uninstall", true);
            if (uninstall != null) uninstall.DeleteSubKey("StarStack", true);
        } catch (Exception ex) { Console.WriteLine("registry: " + ex.Message); }

        // Delayed removal of the still-locked UNINSTALL.exe + folder.
        try {
            var psi = new ProcessStartInfo("cmd.exe",
                    "/c timeout /t 4 /nobreak >nul & rmdir /s /q \"" + dest + "\"");
            psi.UseShellExecute = false;
            psi.CreateNoWindow = true;
            Process.Start(psi);
        } catch {}
    }
}
