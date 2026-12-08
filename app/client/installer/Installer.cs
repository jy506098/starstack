// INSTALL.exe = this exe + appended zip (the app-image). Self-extracts to
// %LOCALAPPDATA%\Programs\StarStack, creates shortcuts, writes the HKCU
// Uninstall entry so Settings > Apps shows "StarStack".
using System;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Text;

class Installer {
    [STAThread]
    static void Main() {
        try { Run(); }
        catch (Exception ex) { File.WriteAllText("install-error.txt", ex.ToString()); }
    }
    static void Run() {
        Console.OutputEncoding = System.Text.Encoding.UTF8;
        string self = System.Reflection.Assembly.GetExecutingAssembly().Location;
        string dest = Path.Combine(Environment.GetFolderPath(
                Environment.SpecialFolder.LocalApplicationData), "Programs", "StarStack");

        Console.WriteLine("[1/5] extracting app...");
        byte[] bytes = File.ReadAllBytes(self);
        int off = FindZip(bytes);
        if (off < 0) { Console.WriteLine("no embedded zip found"); Environment.ExitCode = 1; return; }
        if (Directory.Exists(dest)) Directory.Delete(dest, true);
        Directory.CreateDirectory(dest);
        using (var ms = new MemoryStream(bytes, off, bytes.Length - off))
        using (var zip = new ZipArchive(ms, ZipArchiveMode.Update, true))
            foreach (var e in zip.Entries) {
                string target = Path.Combine(dest, e.FullName);
                if (e.FullName.EndsWith("/") || e.FullName.EndsWith("\\")) { Directory.CreateDirectory(target); continue; }
                Directory.CreateDirectory(Path.GetDirectoryName(target));
                using (var src = e.Open()) using (var dst = File.Create(target)) src.CopyTo(dst);
            }

        Console.WriteLine("[2/5] preparing data dir...");
        string data = Path.Combine(Environment.GetFolderPath(
                Environment.SpecialFolder.LocalApplicationData), "StarStack", "data");
        Directory.CreateDirectory(Path.Combine(data, "avatars"));
        string bundled = Path.Combine(dest, "app", "data");
        if (Directory.Exists(bundled))
            foreach (var f in Directory.GetFiles(bundled)) {
                string t = Path.Combine(data, Path.GetFileName(f));
                if (!File.Exists(t)) File.Copy(f, t);
            }

        // 带控制台的启动器：jpackage 的 app-image 没有控制台窗口，启动失败
        // (端口被占用等) 会静默退出，用户只看到"双击没反应"。
        // 这个 .bat 会把日志写到 StarStack-startup.log，出错时能直接看到原因。
        try {
            string launcher = Path.Combine(dest, "启动.bat");
            File.WriteAllText(launcher,
                "@echo off
" +
                "chcp 65001 > nul
" +
                "title StarStack
" +
                "cd /d \"" + dest + "\"
" +
                "if exist \"" + Path.Combine(dest, "StarStack.exe") \" (
" +
                "    \"" + Path.Combine(dest, "StarStack.exe") + "\"
" +
                ") else (
" +
                "    echo [错误] 未找到 StarStack.exe
" +
                "    pause
" +
                "    exit /b 1
" +
                ")
" +
                "echo.
" +
                "echo 服务已启动。关闭本窗口会中断服务，按 Ctrl+C 可停止。
" +
                "echo 日志: \"" + Path.Combine(dest, "StarStack-startup.log") + "\"
" +
                "echo.
" +
                "pause
", Encoding.UTF8);
            Console.WriteLine("      launcher: " + launcher);
        } catch (Exception ex) { Console.WriteLine("launcher skipped: " + ex.Message); }

        Console.WriteLine("[3/5] creating shortcuts...");
        try {
            dynamic ws = Activator.CreateInstance(
                    Type.GetTypeFromProgID("WScript.Shell"));
            foreach (var d in new[] {
                    Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory),
                    Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), "StarStack") }) {
                Directory.CreateDirectory(d);
                dynamic s = ws.CreateShortcut(Path.Combine(d, "StarStack.lnk"));
                // 指向带控制台的启动器：启动失败时用户能看到错误信息，
                // 而不是窗口闪一下就没了（"软件打不开"）。
                string bat = Path.Combine(dest, "启动.bat");
                s.TargetPath = File.Exists(bat) ? bat : Path.Combine(dest, "StarStack.exe");
                s.WorkingDirectory = dest;
                s.Save();
            }
        } catch (Exception ex) { Console.WriteLine("shortcut skipped: " + ex.Message); }

        Console.WriteLine("[4/5] writing registry (Settings > Apps)...");
        var key = Microsoft.Win32.Registry.CurrentUser.CreateSubKey(
                @"Software\Microsoft\Windows\CurrentVersion\Uninstall\StarStack", true);
        key.SetValue("DisplayName", "StarStack");
        key.SetValue("DisplayVersion", "1.0.0");
        key.SetValue("Publisher", "StarStack");
        key.SetValue("DisplayIcon", Path.Combine(dest, "StarStack.exe") + ",0");
        key.SetValue("UninstallString", "\"" + Path.Combine(dest, "UNINSTALL.exe") + "\"");
        key.SetValue("InstallLocation", dest);
        key.SetValue("NoModify", 1, Microsoft.Win32.RegistryValueKind.DWord);
        key.SetValue("NoRepair", 1, Microsoft.Win32.RegistryValueKind.DWord);
        long size = new DirectoryInfo(dest).EnumerateFiles("*", SearchOption.AllDirectories)
                .Sum(f => f.Length) / 1024;
        key.SetValue("EstimatedSize", (int)size, Microsoft.Win32.RegistryValueKind.DWord);
        key.Close();

        Console.WriteLine("[5/5] done. StarStack now shows in Settings > Apps.");
    }

    static int FindZip(byte[] b) {
        for (int i = 0; i < b.Length - 3; i++)
            if (b[i] == 0x50 && b[i+1] == 0x4B && b[i+2] == 0x03 && b[i+3] == 0x04) return i;
        return -1;
    }
}
